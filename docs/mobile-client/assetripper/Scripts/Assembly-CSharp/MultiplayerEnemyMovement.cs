using System;
using System.Collections;
using DG.Tweening;
using TMPro;
using UnityEngine;

public class MultiplayerEnemyMovement : MonoBehaviour
{
	public AllReferencesManager referencesManager;

	[Header("MOVEMENT INTERPOLATION")]
	public float timeInterMov = 0.1f;

	public Ease easeInterMov = Ease.Linear;

	[Header("ROTATION INTERPOLATION")]
	public float timeInterRot = 0.1f;

	public Ease easeInterRot = Ease.Linear;

	[Header("UI")]
	public TextMeshPro infoText;

	[Header("Enemies Health Bar")]
	public GameObject canvasEnemy;

	public Transform healthBarEnemy;

	public GameObject star1;

	public GameObject star2;

	public GameObject star3;

	private PlayerPrefs_Players playerPrefs_Players;

	[HideInInspector]
	public string playerName = "War.io";

	[HideInInspector]
	public int playerScore;

	private float passedTime;

	private MeshRenderer thisMesh;

	private DOTweenAnimation tweenDamage;

	private Color32 StartColor;

	private void Awake()
	{
		playerPrefs_Players = GameObject.FindWithTag("Players_Manager").GetComponent<PlayerPrefs_Players>();
	}

	public void NextUpdate(Vector3 position, Vector3 rotation, float healthPercent, int exp, bool isProtected)
	{
		NextUpdate_Position(position, rotation);
		NextUpdate_Info(healthPercent, exp, isProtected);
	}

	public void NextUpdate_Position(Vector3 position, Vector3 rotation)
	{
		referencesManager.thisTr.DOKill();
		Move(position);
		Rotate(rotation);
	}

	public void NextUpdate_Info(float healthPercent, int exp, bool isProtected)
	{
		SetScore(exp);
		SetHealth(healthPercent);
		if (isProtected && !referencesManager.protection_Manager.isProtected)
		{
			referencesManager.protection_Manager.StartProtection();
		}
		else if (!isProtected && referencesManager.protection_Manager.isProtected)
		{
			referencesManager.protection_Manager.StopProtection();
		}
		referencesManager.upgradeManager.SetExp(exp);
	}

	private void Move(Vector3 position)
	{
		if (base.gameObject.activeInHierarchy)
		{
			referencesManager.thisTr.DOMove(position, timeInterMov).SetEase(easeInterMov);
			if (referencesManager.rotateType == RotateType.ROLLING)
			{
				StopCoroutine("Roll");
				StartCoroutine("Roll", position);
			}
		}
	}

	private void Rotate(Vector3 rotation)
	{
		referencesManager.rotateTr.DORotate(rotation, timeInterRot).SetEase(easeInterRot);
	}

	private IEnumerator Roll(Vector3 position)
	{
		float distance = Vector3.Distance(referencesManager.thisTr.position, position);
		passedTime = 0f;
		while (passedTime <= timeInterMov)
		{
			passedTime += Time.deltaTime;
			referencesManager.rollingTr.Rotate(Vector3.Cross(Vector3.up, position - referencesManager.thisTr.position), distance * 360f / ((float)Math.PI * referencesManager.thisTr.localScale.x) * Time.deltaTime, Space.World);
			yield return null;
		}
	}

	public void Die()
	{
		if (referencesManager.visibilityManager.isVisible)
		{
			referencesManager.audio_Manager.Lose();
			referencesManager.particles_Manager.PlayLoseParticle(referencesManager.thisTr.position);
		}
		base.gameObject.SetActive(value: false);
	}

	public void SetStars(int stars)
	{
		switch (stars)
		{
		case 3:
			star3.SetActive(value: true);
			break;
		case 2:
			star2.SetActive(value: true);
			break;
		case 1:
			star1.SetActive(value: true);
			break;
		}
	}

	public void SetName(string name)
	{
		playerName = name;
		UpdateNameText();
	}

	public void SetScore(int score)
	{
		playerScore = score;
		UpdateNameText();
	}

	public void SetHealth(float healthPercent)
	{
		Vector3 localScale = healthBarEnemy.localScale;
		healthBarEnemy.localScale = new Vector3(healthPercent, localScale.y, localScale.z);
	}

	private void UpdateNameText()
	{
		infoText.text = playerName + " (" + PrettyScore.BeautifyScore(playerScore) + ")";
	}

	public void SetSelectedBody(string name)
	{
		string bodyName = null;
		bool flag = false;
		for (int i = 0; i < playerPrefs_Players.AllShopPlayers.Count; i++)
		{
			if (playerPrefs_Players.AllShopPlayers[i].columnName.Equals(name))
			{
				bodyName = playerPrefs_Players.AllShopPlayers[i].columnName;
				flag = true;
				break;
			}
		}
		if (!flag)
		{
			bodyName = playerPrefs_Players.AllShopPlayers[0].columnName;
			MonoBehaviour.print("No Player Found");
		}
		DeactivateChilds(base.transform.Find("Mesh").Find("Bodies"));
		ActivateChilds(base.transform.Find("Mesh").Find("Bodies").Find(bodyName));
		base.transform.GetComponent<AllReferencesManager>().SetRotationType(playerPrefs_Players.ReturnRotateType(bodyName), base.transform.Find("Mesh").Find("Bodies").Find(bodyName));
		base.transform.GetComponent<AllReferencesManager>().InitiazeTransforms();
	}

	private void DeactivateChilds(Transform parent)
	{
		Transform[] componentsInChildren = parent.GetComponentsInChildren<Transform>(includeInactive: true);
		for (int i = 1; i < componentsInChildren.Length; i++)
		{
			componentsInChildren[i].gameObject.SetActive(value: false);
		}
	}

	private void ActivateChilds(Transform parent)
	{
		Transform[] componentsInChildren = parent.GetComponentsInChildren<Transform>(includeInactive: true);
		for (int i = 0; i < componentsInChildren.Length; i++)
		{
			componentsInChildren[i].gameObject.SetActive(value: true);
		}
		SetUpMeshValues(parent);
	}

	public void SetUpMeshValues(Transform target)
	{
		thisMesh = target.GetComponent<MeshRenderer>();
		tweenDamage = target.GetComponent<DOTweenAnimation>();
		StartColor = thisMesh.material.color;
	}

	public void DamageTween()
	{
		ResetColor();
		tweenDamage.DORestart();
	}

	private void ResetColor()
	{
		thisMesh.material.color = StartColor;
	}
}
