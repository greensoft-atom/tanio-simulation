using System;
using UnityEngine.Playables;

namespace UnityEngine.Timeline;

public class DirectorControlPlayable : PlayableBehaviour
{
	public PlayableDirector director;

	public static ScriptPlayable<DirectorControlPlayable> Create(PlayableGraph graph, PlayableDirector director)
	{
		if (director == null)
		{
			return ScriptPlayable<DirectorControlPlayable>.Null;
		}
		ScriptPlayable<DirectorControlPlayable> result = ScriptPlayable<DirectorControlPlayable>.Create(graph);
		result.GetBehaviour().director = director;
		return result;
	}

	public override void PrepareFrame(Playable playable, FrameData info)
	{
		if (director == null || !director.isActiveAndEnabled || director.playableAsset == null)
		{
			return;
		}
		if (director.playableGraph.IsValid())
		{
			int rootPlayableCount = director.playableGraph.GetRootPlayableCount();
			for (int i = 0; i < rootPlayableCount; i++)
			{
				Playable rootPlayable = director.playableGraph.GetRootPlayable(i);
				if (rootPlayable.IsValid())
				{
					rootPlayable.SetSpeed(info.effectiveSpeed);
				}
			}
		}
		if (info.evaluationType == FrameData.EvaluationType.Evaluate)
		{
			if (Application.isPlaying)
			{
				director.Pause();
			}
			UpdateTime(playable);
			director.Evaluate();
		}
		else if (Application.isPlaying)
		{
			if (playable.GetTime() < director.time)
			{
				UpdateTime(playable);
			}
			director.Play();
		}
	}

	public override void OnBehaviourPlay(Playable playable, FrameData info)
	{
		if (director != null && director.playableAsset != null)
		{
			UpdateTime(playable);
			director.Evaluate();
			director.Play();
		}
	}

	public override void OnBehaviourPause(Playable playable, FrameData info)
	{
		if (director != null && director.playableAsset != null)
		{
			director.Stop();
		}
	}

	private void UpdateTime(Playable playable)
	{
		double num = Math.Max(0.1, director.playableAsset.duration);
		switch (director.extrapolationMode)
		{
		case DirectorWrapMode.Hold:
			director.time = Math.Min(num, Math.Max(0.0, playable.GetTime()));
			break;
		case DirectorWrapMode.Loop:
			director.time = Math.Max(0.0, playable.GetTime() % num);
			break;
		case DirectorWrapMode.None:
			director.time = playable.GetTime();
			break;
		}
	}
}
