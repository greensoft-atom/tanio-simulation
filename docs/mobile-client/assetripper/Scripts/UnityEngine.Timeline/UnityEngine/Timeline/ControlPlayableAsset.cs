using System;
using System.Collections.Generic;
using UnityEngine.Playables;

namespace UnityEngine.Timeline;

[Serializable]
[NotKeyable]
public class ControlPlayableAsset : PlayableAsset, IPropertyPreview, ITimelineClipAsset
{
	private static readonly int k_MaxRandInt = 10000;

	[SerializeField]
	public ExposedReference<GameObject> sourceGameObject;

	[SerializeField]
	public GameObject prefabGameObject;

	[SerializeField]
	public bool updateParticle = true;

	[SerializeField]
	public uint particleRandomSeed;

	[SerializeField]
	public bool updateDirector = true;

	[SerializeField]
	public bool updateITimeControl = true;

	[SerializeField]
	public bool searchHierarchy = true;

	[SerializeField]
	public bool active = true;

	[SerializeField]
	public ActivationControlPlayable.PostPlaybackState postPlayback = ActivationControlPlayable.PostPlaybackState.Revert;

	private PlayableAsset m_ControlDirectorAsset;

	private double m_Duration = PlayableBinding.DefaultDuration;

	private bool m_SupportLoop;

	public override double duration => m_Duration;

	public ClipCaps clipCaps => (ClipCaps)(0xC | (m_SupportLoop ? 1 : 0));

	public void OnEnable()
	{
		if (particleRandomSeed == 0)
		{
			particleRandomSeed = (uint)Random.Range(1, k_MaxRandInt);
		}
	}

	public override Playable CreatePlayable(PlayableGraph graph, GameObject go)
	{
		List<Playable> list = new List<Playable>();
		GameObject gameObject = sourceGameObject.Resolve(graph.GetResolver());
		if (prefabGameObject != null)
		{
			Transform parentTransform = ((!(gameObject != null)) ? null : gameObject.transform);
			ScriptPlayable<PrefabControlPlayable> scriptPlayable = PrefabControlPlayable.Create(graph, prefabGameObject, parentTransform);
			gameObject = scriptPlayable.GetBehaviour().prefabInstance;
			list.Add(scriptPlayable);
		}
		m_Duration = PlayableBinding.DefaultDuration;
		m_SupportLoop = false;
		if (gameObject == null)
		{
			return Playable.Create(graph);
		}
		IList<PlayableDirector> directors = GetDirectors(gameObject);
		IList<ParticleSystem> particleSystems = GetParticleSystems(gameObject);
		UpdateDurationAndLoopFlag(directors, particleSystems);
		PlayableDirector component = go.GetComponent<PlayableDirector>();
		if (component != null)
		{
			m_ControlDirectorAsset = component.playableAsset;
		}
		if (go == gameObject && prefabGameObject == null)
		{
			Debug.LogWarning("Control Playable (" + base.name + ") is referencing the same PlayableDirector component than the one in which it is playing.");
			active = false;
			if (!searchHierarchy)
			{
				updateDirector = false;
			}
		}
		if (active)
		{
			CreateActivationPlayable(gameObject, graph, list);
		}
		if (updateDirector)
		{
			SearchHierarchyAndConnectDirector(directors, graph, list);
		}
		if (updateParticle)
		{
			SearchHiearchyAndConnectParticleSystem(particleSystems, graph, list);
		}
		if (updateITimeControl)
		{
			SearchHierarchyAndConnectControlableScripts(GetControlableScripts(gameObject), graph, list);
		}
		return ConnectPlayablesToMixer(graph, list);
	}

	private static Playable ConnectPlayablesToMixer(PlayableGraph graph, List<Playable> playables)
	{
		Playable playable = Playable.Create(graph, playables.Count);
		for (int i = 0; i != playables.Count; i++)
		{
			ConnectMixerAndPlayable(graph, playable, playables[i], i);
		}
		playable.SetPropagateSetTime(value: true);
		return playable;
	}

	private void CreateActivationPlayable(GameObject root, PlayableGraph graph, List<Playable> outplayables)
	{
		ScriptPlayable<ActivationControlPlayable> scriptPlayable = ActivationControlPlayable.Create(graph, root, postPlayback);
		if (scriptPlayable.IsValid())
		{
			outplayables.Add(scriptPlayable);
		}
	}

	private void SearchHiearchyAndConnectParticleSystem(IEnumerable<ParticleSystem> particleSystems, PlayableGraph graph, List<Playable> outplayables)
	{
		foreach (ParticleSystem particleSystem in particleSystems)
		{
			if (particleSystem != null)
			{
				outplayables.Add(ParticleControlPlayable.Create(graph, particleSystem, particleRandomSeed));
			}
		}
	}

	private void SearchHierarchyAndConnectDirector(IEnumerable<PlayableDirector> directors, PlayableGraph graph, List<Playable> outplayables)
	{
		foreach (PlayableDirector director in directors)
		{
			if (director != null && director.playableAsset != m_ControlDirectorAsset)
			{
				outplayables.Add(DirectorControlPlayable.Create(graph, director));
			}
		}
	}

	private static void SearchHierarchyAndConnectControlableScripts(IEnumerable<MonoBehaviour> controlableScripts, PlayableGraph graph, List<Playable> outplayables)
	{
		foreach (MonoBehaviour controlableScript in controlableScripts)
		{
			outplayables.Add(TimeControlPlayable.Create(graph, (ITimeControl)controlableScript));
		}
	}

	private static void ConnectMixerAndPlayable(PlayableGraph graph, Playable mixer, Playable playable, int portIndex)
	{
		graph.Connect(playable, 0, mixer, portIndex);
		mixer.SetInputWeight(playable, 1f);
	}

	private IList<ParticleSystem> GetParticleSystems(GameObject gameObject)
	{
		List<ParticleSystem> list = new List<ParticleSystem>();
		if (gameObject != null)
		{
			ParticleSystem component = gameObject.GetComponent<ParticleSystem>();
			if (component != null)
			{
				list.Add(component);
			}
			else if (searchHierarchy)
			{
				int childCount = gameObject.transform.childCount;
				for (int i = 0; i < childCount; i++)
				{
					IList<ParticleSystem> particleSystems = GetParticleSystems(gameObject.transform.GetChild(i).gameObject);
					foreach (ParticleSystem item in particleSystems)
					{
						list.Add(item);
					}
				}
			}
		}
		return list;
	}

	private IList<PlayableDirector> GetDirectors(GameObject gameObject)
	{
		List<PlayableDirector> list = new List<PlayableDirector>();
		if (gameObject != null)
		{
			if (searchHierarchy)
			{
				PlayableDirector[] componentsInChildren = gameObject.GetComponentsInChildren<PlayableDirector>(includeInactive: true);
				PlayableDirector[] array = componentsInChildren;
				foreach (PlayableDirector item in array)
				{
					list.Add(item);
				}
			}
			else
			{
				PlayableDirector component = gameObject.GetComponent<PlayableDirector>();
				if (component != null)
				{
					list.Add(component);
				}
			}
		}
		return list;
	}

	private static IEnumerable<MonoBehaviour> GetControlableScripts(GameObject root)
	{
		if (root == null)
		{
			yield break;
		}
		MonoBehaviour[] componentsInChildren = root.GetComponentsInChildren<MonoBehaviour>();
		foreach (MonoBehaviour script in componentsInChildren)
		{
			if (script is ITimeControl)
			{
				yield return script;
			}
		}
	}

	private void UpdateDurationAndLoopFlag(IList<PlayableDirector> directors, IList<ParticleSystem> particleSystems)
	{
		if (directors.Count == 1 && particleSystems.Count == 0)
		{
			PlayableDirector playableDirector = directors[0];
			if (playableDirector.playableAsset != null)
			{
				m_Duration = playableDirector.playableAsset.duration;
				m_SupportLoop = playableDirector.extrapolationMode == DirectorWrapMode.Loop;
			}
		}
		else if (particleSystems.Count == 1 && directors.Count == 0)
		{
			ParticleSystem particleSystem = particleSystems[0];
			m_Duration = particleSystem.main.duration;
			m_SupportLoop = particleSystem.main.loop;
		}
	}

	public void GatherProperties(PlayableDirector director, IPropertyCollector driver)
	{
		GameObject gameObject = sourceGameObject.Resolve(director);
		if (!(gameObject != null))
		{
			return;
		}
		if (updateParticle)
		{
			IList<ParticleSystem> particleSystems = GetParticleSystems(gameObject);
			foreach (ParticleSystem item in particleSystems)
			{
				driver.AddFromName<ParticleSystem>(item.gameObject, "randomSeed");
				driver.AddFromName<ParticleSystem>(item.gameObject, "autoRandomSeed");
			}
		}
		if (active)
		{
			driver.AddFromName(gameObject, "m_IsActive");
		}
		if (!updateITimeControl)
		{
			return;
		}
		foreach (MonoBehaviour controlableScript in GetControlableScripts(gameObject))
		{
			if (controlableScript is IPropertyPreview propertyPreview)
			{
				propertyPreview.GatherProperties(director, driver);
			}
			else
			{
				driver.AddFromComponent(controlableScript.gameObject, controlableScript);
			}
		}
	}
}
