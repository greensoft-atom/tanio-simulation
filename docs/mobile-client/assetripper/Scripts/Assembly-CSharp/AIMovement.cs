using System;
using System.Collections.Generic;
using DG.Tweening;
using TMPro;
using UnityEngine;

public class AIMovement : MonoBehaviour
{
	private enum MovementStages
	{
		NORMAL = 0,
		HUNT = 1,
		FARM = 2,
		RUN = 3
	}

	[Header("REFERENCES")]
	public AllReferencesManager referencesManager;

	public AudioSource audioSource_fire;

	public AudioClip shoot1;

	public AudioClip shoot2;

	[Header("VALUES")]
	public float rotateSpeed;

	[Header("UI")]
	public TextMeshPro infoText;

	[Header("DEBUG")]
	public bool notInteraclive;

	private bool shootSoundFlag;

	private bool wasShooting;

	private float speedMultiplayer = 1f;

	private float maxVelocity;

	private Transform targetShape;

	private Transform targetEnemy;

	private Vector3 moveDir;

	private Vector3 lookDir;

	private MovementStages currentStage;

	[HideInInspector]
	public float lastTime = -100f;

	private Quaternion destRot;

	private float lastTimeSimpleMove = -100f;

	private float timeBetweenSimpleMove = 1f;

	private float rotSpeedSimpleMove;

	private float lastTimeHuntingMove = -100f;

	private float timeBetweenHuntingMove = 1f;

	private float rotSpeedHuntingMove = 90f;

	private float tempDist;

	private Quaternion lookDirRotation = Quaternion.identity;

	private float lastTimeFarmingMove = -100f;

	private float timeBetweenFarmingMove = 1f;

	private float rotSpeedFarmingMove = 90f;

	private float lastTimeRunningMove = -100f;

	private float timeBetweenRunningMove = 0.5f;

	private float rotSpeedRunningMove = 90f;

	private float startedShootingMobsTime = -100f;

	private float stopShootingMobsTime = -100f;

	private Collider[] hitColliders = new Collider[50];

	private float lastTimeAutoFarm = -100f;

	private MeshRenderer thisMesh;

	private DOTweenAnimation tweenDamage;

	private Color32 StartColor;

	public string displayName { get; set; }

	public bool canPlay { get; set; }

	private void Awake()
	{
		canPlay = false;
	}

	private void Start()
	{
		maxVelocity = referencesManager.statsManager.movementSpeed / referencesManager.thisRb.mass / referencesManager.thisRb.drag;
	}

	private void OnDrawGizmos()
	{
		if (!(referencesManager == null) && !(referencesManager.thisTr == null) && canPlay)
		{
			if (currentStage == MovementStages.NORMAL)
			{
				Gizmos.color = Color.white;
			}
			else if (currentStage == MovementStages.HUNT)
			{
				Gizmos.color = Color.red;
			}
			else if (currentStage == MovementStages.FARM)
			{
				Gizmos.color = Color.green;
			}
			else if (currentStage == MovementStages.RUN)
			{
				Gizmos.color = Color.blue;
			}
		}
	}

	private void Update()
	{
		if (notInteraclive)
		{
			return;
		}
		if (referencesManager.visibilityManager.isVisible)
		{
			canPlay = true;
		}
		if (!canPlay)
		{
			AutoFarm();
			return;
		}
		if (referencesManager.rotateType == RotateType.ROLLING)
		{
			referencesManager.rollingTr.Rotate(Vector3.Cross(Vector3.up, referencesManager.thisRb.velocity), referencesManager.thisRb.velocity.magnitude * 360f / ((float)Math.PI * 4f * referencesManager.thisTr.localScale.x) * Time.deltaTime, Space.World);
		}
		if (lookDir != Vector3.zero)
		{
			destRot = Quaternion.LookRotation(lookDir, Vector3.up);
			referencesManager.rotateTr.rotation = Quaternion.RotateTowards(referencesManager.rotateTr.rotation, destRot, rotateSpeed * Time.deltaTime);
		}
		if (Time.time - lastTime <= 1f)
		{
			return;
		}
		lastTime = Time.time;
		CheckForTarget();
		if (targetEnemy != null)
		{
			if (referencesManager.statsManager.health < 20f || referencesManager.statsManager.health < referencesManager.statsManager.maxHealth / 8f)
			{
				currentStage = MovementStages.RUN;
			}
			else
			{
				currentStage = MovementStages.HUNT;
			}
		}
		else if (targetShape != null)
		{
			currentStage = MovementStages.FARM;
		}
		else
		{
			currentStage = MovementStages.NORMAL;
		}
	}

	private void FixedUpdate()
	{
		if (!notInteraclive && canPlay)
		{
			Move();
			if (referencesManager.thisRb.velocity.magnitude > maxVelocity)
			{
				referencesManager.thisRb.velocity = referencesManager.thisRb.velocity.normalized * maxVelocity;
			}
			if (referencesManager.thisRb.position.x < 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().x)
			{
				referencesManager.thisRb.position = new Vector3(0f - referencesManager.gameValues_Manager.ReturnLevelBounds().x, referencesManager.thisRb.position.y, referencesManager.thisRb.position.z);
				referencesManager.thisRb.velocity = new Vector3(0f, 0f, referencesManager.thisRb.velocity.z);
			}
			else if (referencesManager.thisRb.position.x > referencesManager.gameValues_Manager.ReturnLevelBounds().x)
			{
				referencesManager.thisRb.position = new Vector3(referencesManager.gameValues_Manager.ReturnLevelBounds().x, referencesManager.thisRb.position.y, referencesManager.thisRb.position.z);
				referencesManager.thisRb.velocity = new Vector3(0f, 0f, referencesManager.thisRb.velocity.z);
			}
			if (referencesManager.thisRb.position.z < 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().z)
			{
				referencesManager.thisRb.position = new Vector3(referencesManager.thisRb.position.x, referencesManager.thisRb.position.y, 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().x);
				referencesManager.thisRb.velocity = new Vector3(referencesManager.thisRb.velocity.x, 0f, 0f);
			}
			else if (referencesManager.thisRb.position.z > referencesManager.gameValues_Manager.ReturnLevelBounds().z)
			{
				referencesManager.thisRb.position = new Vector3(referencesManager.thisRb.position.x, referencesManager.thisRb.position.y, referencesManager.gameValues_Manager.ReturnLevelBounds().x);
				referencesManager.thisRb.velocity = new Vector3(referencesManager.thisRb.velocity.x, 0f, 0f);
			}
		}
	}

	public void InitializeValues()
	{
		referencesManager.statsManager.SetUpgradeLevels();
		wasShooting = false;
		displayName = referencesManager.gameValues_Manager.GetName(displayName);
		infoText.text = displayName + " (0)";
		moveDir = new Vector3(UnityEngine.Random.Range(-1f, 1f), 0f, UnityEngine.Random.Range(-1f, 1f));
		referencesManager.upgradeManager.Reset();
		referencesManager.statsManager.Reset();
		int num = 1;
		if (referencesManager.gameController.playerReferencesManager != null)
		{
			num = referencesManager.gameController.playerReferencesManager.upgradeManager.level;
		}
		float num2 = UnityEngine.Random.Range(0f, 1f);
		int num3 = 0;
		num3 = ((!(num2 <= 0.08f)) ? UnityEngine.Random.Range(num - 10, num + 10) : UnityEngine.Random.Range(num + 20, num + 60));
		num += num3;
		if (num < 1)
		{
			num = 1;
		}
		referencesManager.upgradeManager.EarnExp(referencesManager.gameController.GetTotalExpForLevel(num));
		referencesManager.statsManager.ResetHealth();
		referencesManager.statsManager.ResetDead();
	}

	private void Move()
	{
		if (currentStage == MovementStages.NORMAL)
		{
			SimpleMove();
			AvoidWall();
		}
		else if (currentStage == MovementStages.HUNT)
		{
			HuntingMove();
			AvoidWall();
		}
		else if (currentStage == MovementStages.FARM)
		{
			FarmingMove();
			AvoidWall();
		}
		else if (currentStage == MovementStages.RUN)
		{
			RunningMove();
			AvoidWall();
		}
		referencesManager.thisRb.AddForce(moveDir.normalized * referencesManager.statsManager.movementSpeed * speedMultiplayer);
		if (currentStage == MovementStages.HUNT || currentStage == MovementStages.FARM || currentStage == MovementStages.RUN)
		{
			Shoot();
		}
		else if (wasShooting)
		{
			wasShooting = false;
			StopShooting();
		}
	}

	private void SimpleMove()
	{
		speedMultiplayer = 1f;
		if (Time.time - lastTimeSimpleMove >= timeBetweenSimpleMove)
		{
			lastTimeSimpleMove = Time.time;
			float num = UnityEngine.Random.Range(0f, 1f);
			if (num <= 0.25f)
			{
				rotSpeedSimpleMove = 0f;
			}
			else if (num <= 0.5f)
			{
				rotSpeedSimpleMove = 20f;
			}
			else if (num <= 0.75f)
			{
				rotSpeedSimpleMove = 50f;
			}
			else
			{
				rotSpeedSimpleMove = 100f;
			}
			if (UnityEngine.Random.Range(0, 2) == 0)
			{
				rotSpeedSimpleMove *= -1f;
			}
		}
		moveDir = Quaternion.Euler(0f, rotSpeedSimpleMove * Time.deltaTime, 0f) * moveDir;
		moveDir.y = 0f;
	}

	private void HuntingMove()
	{
		speedMultiplayer = 1f;
		moveDir = targetEnemy.position - referencesManager.thisTr.position;
		moveDir.y = 0f;
		lookDir = lookDirRotation * moveDir;
		tempDist = Vector3.Distance(referencesManager.thisTr.position, targetEnemy.position);
		if (tempDist <= 6f)
		{
			rotSpeedHuntingMove = 120f;
		}
		else if (Time.time - lastTimeHuntingMove >= timeBetweenHuntingMove)
		{
			timeBetweenHuntingMove = UnityEngine.Random.Range(0.5f, 4f);
			lastTimeHuntingMove = Time.time;
			if (tempDist <= 8f)
			{
				rotSpeedHuntingMove = 90f + UnityEngine.Random.Range(0f, 40f);
			}
			else if (tempDist <= 12f)
			{
				rotSpeedHuntingMove = 60f + UnityEngine.Random.Range(0f, 30f);
			}
			else if (tempDist <= 15f)
			{
				rotSpeedHuntingMove = 30f + UnityEngine.Random.Range(0f, 20f);
			}
			else
			{
				rotSpeedHuntingMove = UnityEngine.Random.Range(-10f, 10f);
			}
			lookDirRotation = referencesManager.gameController.GetDifficulty_RandomLookDir();
		}
		moveDir = Quaternion.Euler(0f, rotSpeedHuntingMove, 0f) * moveDir;
		moveDir.y = 0f;
	}

	private void FarmingMove()
	{
		moveDir = targetShape.position - referencesManager.thisTr.position;
		moveDir.y = 0f;
		lookDir = moveDir;
		tempDist = Vector3.Distance(referencesManager.thisTr.position, targetShape.position);
		if (tempDist <= 6f)
		{
			speedMultiplayer = 0.5f;
			rotSpeedFarmingMove = 120f;
		}
		else if (tempDist >= 10f)
		{
			speedMultiplayer = 0.5f;
			rotSpeedFarmingMove = 0f;
		}
		else if (Time.time - lastTimeFarmingMove >= timeBetweenFarmingMove)
		{
			timeBetweenFarmingMove = UnityEngine.Random.Range(0.5f, 1f);
			lastTimeFarmingMove = Time.time;
			rotSpeedFarmingMove = 90f;
			speedMultiplayer = 0.2f;
		}
		moveDir = Quaternion.Euler(0f, rotSpeedFarmingMove, 0f) * moveDir;
		moveDir.y = 0f;
	}

	private void RunningMove()
	{
		moveDir = referencesManager.thisTr.position - targetEnemy.position;
		moveDir.y = 0f;
		lookDir = lookDirRotation * moveDir * -1f;
		tempDist = Vector3.Distance(referencesManager.thisTr.position, targetEnemy.position);
		if (Time.time - lastTimeRunningMove >= timeBetweenRunningMove)
		{
			lastTimeRunningMove = Time.time;
			if (tempDist <= 6f)
			{
				rotSpeedRunningMove = UnityEngine.Random.Range(-20f, 20f);
			}
			else if (tempDist <= 12f)
			{
				rotSpeedRunningMove = UnityEngine.Random.Range(-40f, 40f);
			}
			else if (tempDist <= 20f)
			{
				rotSpeedRunningMove = UnityEngine.Random.Range(-60f, 60f);
			}
			else
			{
				rotSpeedRunningMove = UnityEngine.Random.Range(-80f, 80f);
			}
			speedMultiplayer = referencesManager.gameController.GetDifficulty_RunSpeedMultiplier(tempDist);
			lookDirRotation = referencesManager.gameController.GetDifficulty_RandomLookDir();
		}
		moveDir = Quaternion.Euler(0f, rotSpeedRunningMove, 0f) * moveDir;
		moveDir.y = 0f;
	}

	public void Shoot()
	{
		if (referencesManager.upgradeManager.currentBaseUpgrade.cannonType == CannonType.NO_CANNONS)
		{
			return;
		}
		wasShooting = true;
		if (referencesManager.upgradeManager.currentBaseUpgrade.cannonType == CannonType.NORMAL_CANNONS)
		{
			if (referencesManager.shootManager.Shoot() && referencesManager.visibilityManager.isVisible)
			{
				if (shootSoundFlag)
				{
					audioSource_fire.clip = shoot1;
				}
				else
				{
					audioSource_fire.clip = shoot2;
				}
				shootSoundFlag = !shootSoundFlag;
				audioSource_fire.Play();
			}
		}
		else
		{
			if (referencesManager.upgradeManager.currentBaseUpgrade.cannonType != CannonType.MOB_GENERATING_CANNONS)
			{
				return;
			}
			if (stopShootingMobsTime == -100f)
			{
				if (startedShootingMobsTime == -100f)
				{
					startedShootingMobsTime = Time.time;
					referencesManager.mobGeneratingManager.StartShooting();
				}
				if (Time.time - startedShootingMobsTime >= 2f)
				{
					StopShooting();
				}
			}
			else if (Time.time - stopShootingMobsTime >= 1f)
			{
				startedShootingMobsTime = -100f;
				stopShootingMobsTime = -100f;
			}
		}
	}

	public void StopShooting()
	{
		if (referencesManager.upgradeManager.currentBaseUpgrade.cannonType == CannonType.MOB_GENERATING_CANNONS)
		{
			stopShootingMobsTime = Time.time;
			referencesManager.mobGeneratingManager.StopShooting();
		}
	}

	public void Die()
	{
		if (referencesManager.visibilityManager.isVisible)
		{
			referencesManager.audio_Manager.Lose();
			referencesManager.particles_Manager.PlayLoseParticle(referencesManager.thisTr.position);
		}
		referencesManager.mobGeneratingManager.Stop();
		base.gameObject.SetActive(value: false);
		referencesManager.aiEnemies_Manager.SetEnemy(this);
		ResetColor();
	}

	public void SetExp(float exp)
	{
		if (referencesManager.visibilityManager.isVisible)
		{
			infoText.text = displayName + " (" + PrettyScore.BeautifyScore(exp) + ")";
		}
	}

	public void LevelUp()
	{
		List<UpgradeType> availableUpgrades = referencesManager.upgradeManager.GetAvailableUpgrades();
		if (availableUpgrades.Count > 0)
		{
			int index = UnityEngine.Random.Range(0, availableUpgrades.Count);
			referencesManager.upgradeManager.Upgrade(availableUpgrades[index]);
		}
	}

	private void CheckForTarget()
	{
		targetShape = null;
		targetEnemy = null;
		float num = referencesManager.gameController.huntDistance;
		float num2 = referencesManager.gameController.huntDistance;
		int num3 = Physics.OverlapBoxNonAlloc(referencesManager.thisTr.position, new Vector3(1f, 1f, 1f) * num2, hitColliders, Quaternion.identity, referencesManager.gameController.shapesLayer, QueryTriggerInteraction.Collide);
		if (hitColliders == null || hitColliders.Length == 0)
		{
			return;
		}
		int num4 = 0;
		while (num4 < num3)
		{
			if (num4 >= hitColliders.Length || !(hitColliders[num4] != null))
			{
				continue;
			}
			if (targetEnemy == null && hitColliders[num4].CompareTag("Shape"))
			{
				float num5 = Vector3.Distance(referencesManager.thisTr.position, hitColliders[num4].transform.position);
				if (num5 <= num)
				{
					num = num5;
					targetShape = hitColliders[num4].transform;
				}
			}
			else if (hitColliders[num4].CompareTag("Enemy"))
			{
				Transform transform = hitColliders[num4].transform;
				transform = transform.parent;
				if (transform.gameObject != base.gameObject)
				{
					float num6 = Vector3.Distance(referencesManager.thisTr.position, transform.position);
					if (num6 <= num2)
					{
						num2 = num6;
						targetShape = null;
						targetEnemy = transform;
					}
				}
			}
			num4++;
		}
		if (referencesManager.visibilityManager.isVisible && referencesManager.gameController.player.gameObject.activeInHierarchy)
		{
			float num6 = Vector3.Distance(referencesManager.thisTr.position, referencesManager.gameController.player.position);
			if (num6 <= num2)
			{
				num2 = num6;
				targetShape = null;
				targetEnemy = referencesManager.gameController.player;
			}
		}
	}

	private void AvoidWall()
	{
		bool flag = false;
		bool flag2 = false;
		bool flag3 = false;
		bool flag4 = false;
		if (referencesManager.thisTr.position.x <= 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().x + 5f)
		{
			flag = true;
		}
		else if (referencesManager.thisTr.position.x >= referencesManager.gameValues_Manager.ReturnLevelBounds().x - 5f)
		{
			flag2 = true;
		}
		if (referencesManager.thisTr.position.z <= 0f - referencesManager.gameValues_Manager.ReturnLevelBounds().z + 5f)
		{
			flag3 = true;
		}
		else if (referencesManager.thisTr.position.z >= referencesManager.gameValues_Manager.ReturnLevelBounds().x - 5f)
		{
			flag4 = true;
		}
		if (flag || flag2 || flag3 || flag4)
		{
			Vector3 vector = Vector3.zero;
			if (flag)
			{
				vector = Vector3.right;
			}
			else if (flag2)
			{
				vector = Vector3.left;
			}
			if (flag3)
			{
				vector += Vector3.forward;
			}
			else if (flag4)
			{
				vector += Vector3.back;
			}
			if (Vector3.Dot(vector.normalized, moveDir.normalized) < 0f)
			{
				moveDir = vector;
			}
		}
	}

	private void AutoFarm()
	{
		if (!(Time.time - lastTimeAutoFarm >= 1f))
		{
			return;
		}
		lastTimeAutoFarm = Time.time;
		float num = UnityEngine.Random.Range(0f, 1f);
		if (num <= 0.05f)
		{
			Die();
			return;
		}
		num = UnityEngine.Random.Range(0f, 1f);
		if (num <= 0.25f)
		{
			referencesManager.upgradeManager.EarnExp(UnityEngine.Random.Range(0f, 0f));
		}
		else if (num <= 0.5f)
		{
			referencesManager.upgradeManager.EarnExp(UnityEngine.Random.Range(0f, 25f));
		}
		else if (num <= 0.75f)
		{
			referencesManager.upgradeManager.EarnExp(UnityEngine.Random.Range(25f, 100f));
		}
		else if (num <= 0.95f)
		{
			referencesManager.upgradeManager.EarnExp(UnityEngine.Random.Range(100f, 250f));
		}
		else if (num <= 1f)
		{
			referencesManager.upgradeManager.EarnExp(UnityEngine.Random.Range(250f, 500f));
		}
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

	public void ResetColor()
	{
		thisMesh.material.color = StartColor;
	}
}
